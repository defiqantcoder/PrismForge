package com.prismforge.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.prismforge.app.model.PhotoMetadata
import java.io.File
import java.util.Locale

/**
 * Local EXIF reader & privacy scrubber powered by AndroidX ExifInterface.
 */
object ExifUtils {

    private val tagsToStrip = arrayOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_CAMERA_OWNER_NAME,
        ExifInterface.TAG_LENS_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_SOFTWARE
    )

    fun readMetadata(context: Context, uri: Uri, fallbackWidth: Int, fallbackHeight: Int): PhotoMetadata {
        val fileName = queryDisplayName(context, uri) ?: "IMG_LOCAL.JPG"
        val formatLabel = fileName.substringAfterLast('.', "JPG").uppercase(Locale.US)
        var width = fallbackWidth
        var height = fallbackHeight
        val exifParts = mutableListOf<String>()

        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val exifW = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                val exifH = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                if (exifW > 0 && exifH > 0) {
                    width = exifW
                    height = exifH
                }

                val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
                if (focal > 0.0) {
                    exifParts += String.format(Locale.US, "%.0fmm", focal)
                }

                val aperture = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
                if (aperture > 0.0) {
                    exifParts += String.format(Locale.US, "f/%.1f", aperture)
                }

                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                if (!iso.isNullOrBlank()) {
                    exifParts += "ISO $iso"
                }
            }
        }

        val summary = if (exifParts.isNotEmpty()) {
            exifParts.joinToString(" • ")
        } else {
            "${width}×${height} • On-Device"
        }

        return PhotoMetadata(
            fileName = fileName,
            width = width,
            height = height,
            exifSummary = summary,
            formatLabel = formatLabel
        )
    }

    /**
     * Rotates or mirrors a decoded bitmap according to its EXIF orientation tag.
     */
    fun applyOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    /**
     * Removes GPS coordinates, camera serials, lens info, and timestamps in place.
     */
    fun stripExifInPlace(file: File): Boolean = runCatching {
        val exif = ExifInterface(file.absolutePath)
        tagsToStrip.forEach { tag -> exif.setAttribute(tag, null) }
        exif.saveAttributes()
        true
    }.getOrDefault(false)

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        }
    }.getOrNull()
}
