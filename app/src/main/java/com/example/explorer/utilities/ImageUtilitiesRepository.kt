package com.example.explorer.utilities

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class ImageOutputFormat(val label: String, val ext: String, val mime: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WEBP", "webp", "image/webp")
}

data class ImageProcessOptions(
    val format: ImageOutputFormat = ImageOutputFormat.JPEG,
    val quality: Int = 82,
    val maxDimensionPx: Int = 0, // 0 = keep original
    val rotationDegrees: Int = 0,
    val cropCenterSquare: Boolean = false
)

class ImageUtilitiesRepository(private val context: Context) {

    val outDir: File
        get() = File(context.cacheDir, "explorer_img_tools").apply { mkdirs() }

    suspend fun readExifMetadata(uri: Uri): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val list = mutableListOf<Pair<String, String>>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                val tags = listOf(
                    ExifInterface.TAG_MAKE to "Make",
                    ExifInterface.TAG_MODEL to "Model",
                    ExifInterface.TAG_DATETIME_ORIGINAL to "Taken",
                    ExifInterface.TAG_IMAGE_WIDTH to "Width",
                    ExifInterface.TAG_IMAGE_LENGTH to "Height",
                    ExifInterface.TAG_F_NUMBER to "Aperture",
                    ExifInterface.TAG_EXPOSURE_TIME to "Shutter",
                    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY to "ISO",
                    ExifInterface.TAG_FOCAL_LENGTH to "Focal Length",
                    ExifInterface.TAG_ORIENTATION to "Orientation",
                    ExifInterface.TAG_FLASH to "Flash",
                    ExifInterface.TAG_GPS_LATITUDE to "GPS Lat",
                    ExifInterface.TAG_GPS_LONGITUDE to "GPS Lon",
                    ExifInterface.TAG_SOFTWARE to "Software"
                )
                tags.forEach { (tag, label) ->
                    exif.getAttribute(tag)?.takeIf { it.isNotBlank() }?.let { value ->
                        list += label to value
                    }
                }
            }
        }
        list
    }

    suspend fun processImage(uri: Uri, baseName: String, options: ImageProcessOptions): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                var bmp = decodeScaledBitmap(uri, if (options.maxDimensionPx > 0) options.maxDimensionPx else 8192)
                    ?: error("Cannot decode image.")

                if (options.rotationDegrees % 360 != 0) {
                    val m = Matrix().apply { postRotate(options.rotationDegrees.toFloat()) }
                    val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                    if (rotated !== bmp) bmp.recycle()
                    bmp = rotated
                }

                if (options.cropCenterSquare) {
                    val side = minOf(bmp.width, bmp.height)
                    val x = (bmp.width - side) / 2
                    val y = (bmp.height - side) / 2
                    val cropped = Bitmap.createBitmap(bmp, x, y, side, side)
                    if (cropped !== bmp) bmp.recycle()
                    bmp = cropped
                }

                if (options.maxDimensionPx > 0 && maxOf(bmp.width, bmp.height) > options.maxDimensionPx) {
                    val scale = options.maxDimensionPx.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
                    val w = (bmp.width * scale).toInt().coerceAtLeast(1)
                    val h = (bmp.height * scale).toInt().coerceAtLeast(1)
                    val resized = Bitmap.createScaledBitmap(bmp, w, h, true)
                    if (resized !== bmp) bmp.recycle()
                    bmp = resized
                }

                val cleanName = baseName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val outFile = File(outDir, "${cleanName}_${System.currentTimeMillis()}.${options.format.ext}")
                FileOutputStream(outFile).use { fos ->
                    val compressFmt = when (options.format) {
                        ImageOutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
                        ImageOutputFormat.PNG -> Bitmap.CompressFormat.PNG
                        ImageOutputFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Bitmap.CompressFormat.WEBP_LOSSY
                        } else {
                            @Suppress("DEPRECATION")
                            Bitmap.CompressFormat.WEBP
                        }
                    }
                    bmp.compress(compressFmt, options.quality.coerceIn(10, 100), fos)
                }
                bmp.recycle()
                if (options.format == ImageOutputFormat.JPEG) {
                    copySafeExifAttributes(uri, outFile)
                }
                outFile
            }
        }

    private fun copySafeExifAttributes(sourceUri: Uri, destFile: File) {
        runCatching {
            val tagsToCopy = listOf(
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME_DIGITIZED,
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_GPS_LATITUDE,
                ExifInterface.TAG_GPS_LATITUDE_REF,
                ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_LONGITUDE_REF
            )
            val srcValues = context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                val srcExif = ExifInterface(inp)
                tagsToCopy.mapNotNull { t -> srcExif.getAttribute(t)?.let { t to it } }
            }.orEmpty()
            if (srcValues.isNotEmpty()) {
                val dstExif = ExifInterface(destFile.absolutePath)
                srcValues.forEach { (tag, valStr) -> dstExif.setAttribute(tag, valStr) }
                dstExif.saveAttributes()
            }
        }
    }

    suspend fun setWallpaper(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decodeScaledBitmap(uri, 2560) ?: error("Cannot decode image.")
            try {
                WallpaperManager.getInstance(context).setBitmap(bmp)
            } finally {
                bmp.recycle()
            }
            Unit
        }
    }

    suspend fun batchProcess(uris: List<Pair<Uri, String>>, options: ImageProcessOptions): List<File> =
        withContext(Dispatchers.IO) {
            uris.mapNotNull { (uri, name) ->
                processImage(uri, name, options).getOrNull()
            }
        }

    private fun decodeScaledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }
}
