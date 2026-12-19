package com.pingu.image.data.repository

import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.app.RecoverableSecurityException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.pingu.image.data.model.ExportImageFormat
import com.pingu.image.data.model.ExportedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

enum class CompressionLevel {
    LOW, MEDIUM, HIGH, CUSTOM
}

enum class MarkupTool {
    PEN, HIGHLIGHTER, TEXT, ARROW, BOX, BLUR, PIXELATE
}

data class MarkupStroke(
    val tool: MarkupTool,
    val points: List<Offset>, // Normalized 0f..1f relative to bitmap dimensions
    val colorArgb: Int,
    val strokeWidthRatio: Float // Relative to min(bitmap.width, bitmap.height)
)

data class MarkupTextNote(
    val id: Long,
    val text: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val colorArgb: Int,
    val sizeRatio: Float,
    val hasBackground: Boolean = false
)

sealed interface MarkupElement {
    data class Stroke(val stroke: MarkupStroke) : MarkupElement
    data class Text(val note: MarkupTextNote) : MarkupElement
}

enum class WatermarkMode(val label: String) {
    TILE("Tile"),
    SINGLE("Single")
}

data class WatermarkConfig(
    val text: String = "© Pingu",
    val mode: WatermarkMode = WatermarkMode.TILE,
    val anchorX: Float = 0.80f,
    val anchorY: Float = 0.90f,
    val colorArgb: Int = android.graphics.Color.WHITE,
    val opacity: Float = 0.40f,
    val sizeFraction: Float = 0.055f,
    val rotationDegrees: Float = -30f
)

sealed interface OverwriteImageResult {
    data object Success : OverwriteImageResult
    data class RequiresPermission(val intentSender: IntentSender) : OverwriteImageResult
    data class Failure(val message: String) : OverwriteImageResult
}

fun formatFromMimeType(mimeType: String?): ExportImageFormat =
    when (mimeType?.lowercase()) {
        "image/png" -> ExportImageFormat.PNG
        "image/webp" -> ExportImageFormat.WEBP
        else -> ExportImageFormat.JPEG
    }

class ImageProcessingRepository(private val context: Context) {

    /**
     * Compresses and resizes [bitmap] to [targetWidth] x [targetHeight] using [format] and [qualityPercent].
     * Returns Pair<EncodedByteArray, PreviewBitmap>.
     */
    suspend fun compressImage(
        bitmap: Bitmap,
        qualityPercent: Int,
        targetWidth: Int = bitmap.width,
        targetHeight: Int = bitmap.height,
        format: ExportImageFormat = ExportImageFormat.JPEG
    ): Pair<ByteArray, Bitmap> = withContext(Dispatchers.IO) {
        val safeW = targetWidth.coerceAtLeast(1)
        val safeH = targetHeight.coerceAtLeast(1)

        val scaledBitmap = if (safeW != bitmap.width || safeH != bitmap.height) {
            Bitmap.createScaledBitmap(bitmap, safeW, safeH, true)
        } else {
            bitmap
        }

        val outputStream = ByteArrayOutputStream()
        val compressFormat = toAndroidCompressFormat(format)
        val safeQuality = if (format == ExportImageFormat.PNG) 100 else qualityPercent.coerceIn(5, 100)
        scaledBitmap.compress(compressFormat, safeQuality, outputStream)
        val bytes = outputStream.toByteArray()

        val previewBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: scaledBitmap

        if (scaledBitmap != bitmap && scaledBitmap != previewBitmap) {
            scaledBitmap.recycle()
        }

        Pair(bytes, previewBitmap)
    }

    /**
     * Applies brightness (-1..1), contrast (0.2..2), and saturation (0..2) onto a new bitmap.
     */
    suspend fun applyColorAdjustments(
        bitmap: Bitmap,
        brightness: Float,
        contrast: Float,
        saturation: Float
    ): Bitmap = withContext(Dispatchers.Default) {
        if (brightness == 0f && contrast == 1f && saturation == 1f) {
            return@withContext bitmap
        }
        val output = Bitmap.createBitmap(
            bitmap.width,
            bitmap.height,
            bitmap.config ?: Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(buildColorAdjustMatrix(brightness, contrast, saturation))
            )
        }
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        output
    }

    /**
     * Crops a rectangular, circular, or rounded-corner shape from bitmap using normalized crop coordinates (0..1).
     */
    suspend fun cropShape(
        bitmap: Bitmap,
        rectFNorm: RectF,
        isCircle: Boolean = false,
        cornerRadiusFraction: Float = 0f
    ): Bitmap = withContext(Dispatchers.IO) {
        val left = (rectFNorm.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val top = (rectFNorm.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val right = (rectFNorm.right * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
        val bottom = (rectFNorm.bottom * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)

        val width = right - left
        val height = bottom - top

        val cropped = Bitmap.createBitmap(bitmap, left, top, width, height)

        val clampedRadiusFraction = cornerRadiusFraction.coerceIn(0f, 1f)
        if (!isCircle && clampedRadiusFraction <= 0f) return@withContext cropped

        // Apply Circle or Rounded-Rect Transparency Mask
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        if (isCircle) {
            val radius = minOf(width, height) / 2f
            canvas.drawCircle(width / 2f, height / 2f, radius, paint)
        } else {
            val cornerRadius = computeRoundedCornerRadius(width.toFloat(), height.toFloat(), clampedRadiusFraction)
            canvas.drawRoundRect(
                RectF(0f, 0f, width.toFloat(), height.toFloat()),
                cornerRadius,
                cornerRadius,
                paint
            )
        }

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
     * Checks whether [bitmap] actually contains any non-opaque pixel (e.g. circle/lasso crops or transparent PNGs).
     */
    suspend fun hasTransparentPixels(bitmap: Bitmap): Boolean = withContext(Dispatchers.Default) {
        hasTransparentAlphaPixels(bitmap)
    }

    /**
     * Writes an edited bitmap to a private cache file that can be shared through FileProvider.
     */
    suspend fun cacheBitmapForSharing(
        bitmap: Bitmap,
        format: ExportImageFormat = ExportImageFormat.JPEG
    ): ExportedImage? = withContext(Dispatchers.IO) {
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

        val outputFile = File(directory, "Pingu_$now.${format.extension}")
        try {
            val compressFormat = toAndroidCompressFormat(format)
            val quality = if (format == ExportImageFormat.PNG) 100 else 95
            FileOutputStream(outputFile).use { output ->
                if (!bitmap.compress(compressFormat, quality, output)) {
                    throw IOException("Could not encode image")
                }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputFile
            )
            ExportedImage(uri = uri, mimeType = format.mimeType)
        } catch (e: Throwable) {
            e.printStackTrace()
            outputFile.delete()
            null
        }
    }

    /**
     * Saves bitmap directly to device Pictures/Pingu gallery in [format].
     * When [stripExif] is false and [sourceUri] is provided, preserves EXIF/GPS attributes when supported.
     */
    suspend fun saveBitmapToGallery(
        bitmap: Bitmap,
        fileName: String,
        format: ExportImageFormat = ExportImageFormat.JPEG,
        quality: Int = 95,
        stripExif: Boolean = true,
        sourceUri: Uri? = null
    ): Uri? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.${format.extension}")
            put(MediaStore.MediaColumns.MIME_TYPE, format.mimeType)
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
            val compressFormat = toAndroidCompressFormat(format)
            val safeQuality = if (format == ExportImageFormat.PNG) 100 else quality.coerceIn(5, 100)
            val saved = resolver.openOutputStream(uri)?.use { os: OutputStream ->
                bitmap.compress(compressFormat, safeQuality, os)
            } == true
            if (!saved) throw IOException("Could not encode image")

            if (!stripExif && sourceUri != null && format != ExportImageFormat.PNG) {
                copyExifMetadata(sourceUri, uri)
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

    /**
     * Overwrites [targetUri] in-place using `"wt"` (write-truncate) mode.
     * Returns [OverwriteImageResult.RequiresPermission] when Scoped Storage user consent is needed.
     */
    suspend fun overwriteImage(
        targetUri: Uri,
        bitmap: Bitmap,
        format: ExportImageFormat,
        quality: Int = 95
    ): OverwriteImageResult = withContext(Dispatchers.IO) {
        val encodedBytes = try {
            val stream = ByteArrayOutputStream()
            val compressFormat = toAndroidCompressFormat(format)
            val safeQuality = if (format == ExportImageFormat.PNG) 100 else quality.coerceIn(5, 100)
            if (!bitmap.compress(compressFormat, safeQuality, stream)) {
                return@withContext OverwriteImageResult.Failure("Could not encode image")
            }
            stream.toByteArray()
        } catch (e: Throwable) {
            e.printStackTrace()
            return@withContext OverwriteImageResult.Failure("Could not encode image")
        }

        val resolver = context.contentResolver
        try {
            val out = try {
                resolver.openOutputStream(targetUri, "wt")
            } catch (_: IllegalArgumentException) {
                resolver.openOutputStream(targetUri, "w")
            } ?: return@withContext OverwriteImageResult.Failure("Cannot open original image for writing")

            out.use { os ->
                os.write(encodedBytes)
                os.flush()
            }
            OverwriteImageResult.Success
        } catch (securityException: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val intentSender = MediaStore.createWriteRequest(resolver, listOf(targetUri)).intentSender
                    OverwriteImageResult.RequiresPermission(intentSender)
                } catch (_: Throwable) {
                    OverwriteImageResult.Failure("Cannot overwrite this image; save a copy instead")
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                securityException is RecoverableSecurityException
            ) {
                OverwriteImageResult.RequiresPermission(
                    securityException.userAction.actionIntent.intentSender
                )
            } else {
                OverwriteImageResult.Failure("Permission denied to overwrite image")
            }
        } catch (e: Throwable) {
            e.printStackTrace()
            OverwriteImageResult.Failure("Cannot overwrite this image; save a copy instead")
        }
    }

    private fun copyExifMetadata(sourceUri: Uri, targetUri: Uri) {
        try {
            val sourceExif = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                ExifInterface(stream)
            } ?: return

            context.contentResolver.openFileDescriptor(targetUri, "rw")?.use { pfd ->
                val targetExif = ExifInterface(pfd.fileDescriptor)
                var copiedAny = false
                for (tag in PRESERVED_EXIF_TAGS) {
                    val value = sourceExif.getAttribute(tag)
                    if (!value.isNullOrEmpty()) {
                        targetExif.setAttribute(tag, value)
                        copiedAny = true
                    }
                }
                if (copiedAny) {
                    targetExif.saveAttributes()
                }
            }
        } catch (_: Throwable) {
            // Skip if target format or filesystem does not support EXIF writing
        }
    }

    private fun toAndroidCompressFormat(format: ExportImageFormat): Bitmap.CompressFormat =
        when (format) {
            ExportImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
            ExportImageFormat.PNG -> Bitmap.CompressFormat.PNG
            ExportImageFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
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
     * Bakes all markup [elements] (strokes, shapes, blur/pixelate masks, and text notes) onto a fresh copy of [source].
     */
    suspend fun applyMarkup(
        source: Bitmap,
        elements: List<MarkupElement>,
        cachedBlurred: Bitmap? = null,
        cachedPixelated: Bitmap? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        if (elements.isEmpty()) return@withContext source

        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        val needsBlur = elements.any { it is MarkupElement.Stroke && it.stroke.tool == MarkupTool.BLUR }
        val needsPixel = elements.any { it is MarkupElement.Stroke && it.stroke.tool == MarkupTool.PIXELATE }

        val blurBmp = if (needsBlur) cachedBlurred ?: createBlurredBitmap(source) else null
        val pixelBmp = if (needsPixel) cachedPixelated ?: createPixelatedBitmap(source) else null

        val blurShader = blurBmp?.let {
            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val pixelShader = pixelBmp?.let {
            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }

        drawMarkupElements(
            canvas = canvas,
            width = result.width.toFloat(),
            height = result.height.toFloat(),
            elements = elements,
            blurShader = blurShader,
            pixelShader = pixelShader
        )

        if (blurBmp != null && blurBmp != cachedBlurred) blurBmp.recycle()
        if (pixelBmp != null && pixelBmp != cachedPixelated) pixelBmp.recycle()

        result
    }

    /**
     * Bakes the configured [WatermarkConfig] onto a fresh copy of [source].
     */
    suspend fun applyWatermark(
        source: Bitmap,
        config: WatermarkConfig
    ): Bitmap = withContext(Dispatchers.Default) {
        if (config.text.isBlank()) return@withContext source
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        canvas.clipRect(0f, 0f, result.width.toFloat(), result.height.toFloat())
        drawWatermark(
            canvas = canvas,
            width = result.width.toFloat(),
            height = result.height.toFloat(),
            config = config
        )
        result
    }

    companion object {
        private const val SHARED_IMAGE_DIRECTORY = "shared_images"
        private const val SHARED_IMAGE_MAX_AGE_MS = 24L * 60L * 60L * 1000L

        internal fun hasTransparentAlphaPixels(bitmap: Bitmap): Boolean {
            if (bitmap.isRecycled || !bitmap.hasAlpha() || bitmap.width <= 0 || bitmap.height <= 0) {
                return false
            }
            val w = bitmap.width
            val h = bitmap.height
            val cornerCoords = arrayOf(0 to 0, (w - 1) to 0, 0 to (h - 1), (w - 1) to (h - 1))
            for ((cx, cy) in cornerCoords) {
                if (((bitmap.getPixel(cx, cy) ushr 24) and 0xFF) < 255) {
                    return true
                }
            }
            val sw = minOf(w, 128)
            val sh = minOf(h, 128)
            val sample = if (sw == w && sh == h) bitmap else Bitmap.createScaledBitmap(bitmap, sw, sh, false)
            return try {
                val pixels = IntArray(sw * sh)
                sample.getPixels(pixels, 0, sw, 0, 0, sw, sh)
                hasTransparentAlpha(pixels, sw, sh)
            } finally {
                if (sample !== bitmap) sample.recycle()
            }
        }

        internal fun boxBlurInPlace(bitmap: Bitmap, radius: Int) {
            val w = bitmap.width
            val h = bitmap.height
            if (w < 3 || h < 3 || radius < 1) return

            val pixels = IntArray(w * h)
            val temp = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

            val windowSize = radius * 2 + 1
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

        @Suppress("DEPRECATION")
        private val PRESERVED_EXIF_TAGS = arrayOf(
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_ISO_SPEED_RATINGS,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FLASH,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP
        )

        private fun createReadableTextPaint(
            textSizePx: Float,
            colorArgb: Int,
            alpha: Int,
            hasShadow: Boolean = true
        ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSizePx
            this.color = colorArgb
            this.alpha = alpha.coerceIn(0, 255)
            this.typeface = Typeface.DEFAULT_BOLD
            this.textAlign = Paint.Align.CENTER
            if (hasShadow) {
                val r = android.graphics.Color.red(colorArgb)
                val g = android.graphics.Color.green(colorArgb)
                val b = android.graphics.Color.blue(colorArgb)
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val shadowAlpha = if (luma >= 128f) (alpha * 0.55f).roundToInt() else (alpha * 0.35f).roundToInt()
                val shadowColor = if (luma >= 128f) {
                    android.graphics.Color.argb(shadowAlpha, 0, 0, 0)
                } else {
                    android.graphics.Color.argb(shadowAlpha, 255, 255, 255)
                }
                setShadowLayer(textSizePx * 0.09f, 0f, textSizePx * 0.04f, shadowColor)
            }
        }

        fun measureTextNoteBounds(
            note: MarkupTextNote,
            width: Float,
            height: Float
        ): RectF {
            val minDim = minOf(width, height).coerceAtLeast(1f)
            val textSizePx = (note.sizeRatio.coerceIn(0.02f, 0.14f) * minDim).coerceAtLeast(16f)
            val paint = createReadableTextPaint(textSizePx, note.colorArgb, 255, hasShadow = false)
            val lines = note.text.lines().ifEmpty { listOf("") }
            val fm = paint.fontMetrics
            val lineHeight = fm.descent - fm.ascent
            val maxLineWidth = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
            val padX = textSizePx * 0.45f
            val padY = textSizePx * 0.30f
            val totalWidth = (maxLineWidth + padX * 2f).coerceAtLeast(textSizePx * 1.4f)
            val totalHeight = (lineHeight * lines.size + padY * 2f).coerceAtLeast(textSizePx * 1.4f)
            val cx = note.normalizedX.coerceIn(0f, 1f) * width
            val cy = note.normalizedY.coerceIn(0f, 1f) * height
            return RectF(
                cx - totalWidth / 2f,
                cy - totalHeight / 2f,
                cx + totalWidth / 2f,
                cy + totalHeight / 2f
            )
        }

        fun drawWatermark(
            canvas: Canvas,
            width: Float,
            height: Float,
            config: WatermarkConfig
        ) {
            val label = config.text.trim()
            if (label.isEmpty() || width <= 0f || height <= 0f) return

            val minDim = minOf(width, height)
            val textSizePx = (config.sizeFraction.coerceIn(0.02f, 0.16f) * minDim).coerceAtLeast(14f)
            val alphaInt = (config.opacity.coerceIn(0.05f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            val paint = createReadableTextPaint(textSizePx, config.colorArgb, alphaInt, hasShadow = true)
            val fm = paint.fontMetrics
            val centerBaselineOffset = -(fm.ascent + fm.descent) / 2f

            if (config.mode == WatermarkMode.SINGLE) {
                val cx = config.anchorX.coerceIn(0.03f, 0.97f) * width
                val cy = config.anchorY.coerceIn(0.03f, 0.97f) * height
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(config.rotationDegrees)
                canvas.drawText(label, 0f, centerBaselineOffset, paint)
                canvas.restore()
                return
            }

            val textWidth = paint.measureText(label)
            val (stepX, stepY) = computeWatermarkTileStep(textWidth, textSizePx, minDim)
            val radius = hypot(width, height) * 0.72f

            canvas.save()
            canvas.translate(width / 2f, height / 2f)
            canvas.rotate(config.rotationDegrees)

            var rowIndex = 0
            var y = -radius
            while (y <= radius) {
                val stagger = if (rowIndex % 2 == 1) stepX * 0.5f else 0f
                var x = -radius - stepX + stagger
                while (x <= radius + stepX) {
                    canvas.drawText(label, x, y + centerBaselineOffset, paint)
                    x += stepX
                }
                y += stepY
                rowIndex++
            }
            canvas.restore()
        }

        private fun drawTextNote(
            canvas: Canvas,
            note: MarkupTextNote,
            width: Float,
            height: Float,
            selected: Boolean
        ) {
            if (note.text.isEmpty()) return
            val minDim = minOf(width, height)
            val textSizePx = (note.sizeRatio.coerceIn(0.02f, 0.14f) * minDim).coerceAtLeast(16f)
            val paint = createReadableTextPaint(
                textSizePx = textSizePx,
                colorArgb = note.colorArgb,
                alpha = 255,
                hasShadow = !note.hasBackground
            )
            val bounds = measureTextNoteBounds(note, width, height)

            if (note.hasBackground) {
                val r = android.graphics.Color.red(note.colorArgb)
                val g = android.graphics.Color.green(note.colorArgb)
                val b = android.graphics.Color.blue(note.colorArgb)
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = if (luma >= 128f) {
                        android.graphics.Color.argb(200, 18, 18, 18)
                    } else {
                        android.graphics.Color.argb(215, 245, 245, 245)
                    }
                }
                val corner = textSizePx * 0.35f
                canvas.drawRoundRect(bounds, corner, corner, bgPaint)
            }

            if (selected) {
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(2f, minDim * 0.004f)
                    color = android.graphics.Color.YELLOW
                }
                val corner = textSizePx * 0.35f
                canvas.drawRoundRect(bounds, corner, corner, framePaint)
            }

            val lines = note.text.lines()
            val fm = paint.fontMetrics
            val lineHeight = fm.descent - fm.ascent
            val cx = bounds.centerX()
            val totalTextHeight = lineHeight * lines.size
            var baselineY = bounds.centerY() - totalTextHeight / 2f - fm.ascent
            for (line in lines) {
                canvas.drawText(line, cx, baselineY, paint)
                baselineY += lineHeight
            }
        }

        fun drawMarkupElements(
            canvas: Canvas,
            width: Float,
            height: Float,
            elements: List<MarkupElement>,
            blurShader: BitmapShader?,
            pixelShader: BitmapShader?,
            selectedTextId: Long? = null
        ) {
            if (elements.isEmpty() || width <= 0f || height <= 0f) return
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

            for (element in elements) {
                if (element is MarkupElement.Text) {
                    drawTextNote(
                        canvas = canvas,
                        note = element.note,
                        width = width,
                        height = height,
                        selected = element.note.id == selectedTextId
                    )
                    continue
                }

                val stroke = (element as MarkupElement.Stroke).stroke
                val pts = stroke.points
                if (pts.isEmpty()) continue

                val strokePx = (stroke.strokeWidthRatio * minDim).coerceAtLeast(4f)
                val activeShader = when (stroke.tool) {
                    MarkupTool.BLUR -> blurShader
                    MarkupTool.PIXELATE -> pixelShader
                    else -> null
                }
                val alpha = if (stroke.tool == MarkupTool.HIGHLIGHTER) 110 else 255

                strokePaint.shader = activeShader
                strokePaint.color = if (activeShader == null) stroke.colorArgb else android.graphics.Color.WHITE
                strokePaint.alpha = alpha
                strokePaint.strokeWidth = strokePx

                when (stroke.tool) {
                    MarkupTool.BOX -> {
                        if (pts.size >= 2) {
                            val start = pts.first()
                            val end = pts.last()
                            val left = minOf(start.x, end.x) * width
                            val top = minOf(start.y, end.y) * height
                            val right = maxOf(start.x, end.x) * width
                            val bottom = maxOf(start.y, end.y) * height
                            canvas.drawRect(left, top, right, bottom, strokePaint)
                        }
                    }
                    MarkupTool.ARROW -> {
                        if (pts.size >= 2) {
                            val startX = pts.first().x * width
                            val startY = pts.first().y * height
                            val endX = pts.last().x * width
                            val endY = pts.last().y * height
                            canvas.drawLine(startX, startY, endX, endY, strokePaint)
                            computeArrowHeadPoints(startX, startY, endX, endY, strokePx)?.let { head ->
                                canvas.drawLine(endX, endY, head.leftX, head.leftY, strokePaint)
                                canvas.drawLine(endX, endY, head.rightX, head.rightY, strokePaint)
                            }
                        }
                    }
                    MarkupTool.TEXT -> Unit
                    MarkupTool.PEN, MarkupTool.HIGHLIGHTER, MarkupTool.BLUR, MarkupTool.PIXELATE -> {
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
    }
}
