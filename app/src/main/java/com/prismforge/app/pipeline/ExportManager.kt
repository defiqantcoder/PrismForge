package com.prismforge.app.pipeline

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.prismforge.app.data.ExifUtils
import com.prismforge.app.model.ExportFormat
import com.prismforge.app.model.ExportSettings
import com.prismforge.app.model.PhotoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.max

data class ExportResult(
    val success: Boolean,
    val outputUri: Uri? = null,
    val displayPath: String? = null,
    val bytesWritten: Long = 0L,
    val error: String? = null
)

/**
 * Handles local export to MediaStore (Pictures/PrismForge) and privacy-safe sharing
 * with optional EXIF metadata stripping enabled by default.
 */
object ExportManager {

    fun estimateFileSizeMb(metadata: PhotoMetadata, settings: ExportSettings): Float {
        val pixels = max(1L, metadata.width.toLong() * metadata.height.toLong()).toFloat()
        val bytesPerPixel = when (settings.format) {
            ExportFormat.PNG -> 1.65f
            ExportFormat.JPEG -> 0.08f + (settings.quality / 100f).let { it * it } * 0.36f
            ExportFormat.WEBP -> 0.05f + (settings.quality / 100f).let { it * it } * 0.24f
        }
        return ((pixels * bytesPerPixel) / (1024f * 1024f)).coerceAtLeast(0.2f)
    }

    fun formatEstimatedSize(mb: Float): String = String.format(Locale.US, "~%.1f MB", mb)

    suspend fun saveToDevice(
        context: Context,
        bitmap: Bitmap,
        metadata: PhotoMetadata,
        settings: ExportSettings
    ): ExportResult = withContext(Dispatchers.IO) {
        try {
            val baseName = metadata.fileName.substringBeforeLast('.')
            val outFileName = "${baseName}_prismforge.${settings.format.extension}"

            // Write to temporary file first so ExifInterface can strip metadata reliably.
            val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val tempFile = File(cacheDir, outFileName)
            try {
                FileOutputStream(tempFile).use { fos ->
                    bitmap.compress(settings.format.toCompressFormat(), settings.quality, fos)
                }

                if (settings.stripExif && (settings.format == ExportFormat.JPEG || settings.format == ExportFormat.WEBP)) {
                    ExifUtils.stripExifInPlace(tempFile)
                }

                val resolver = context.contentResolver
                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, outFileName)
                    put(MediaStore.Images.Media.MIME_TYPE, settings.format.mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/PrismForge"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }

                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return@withContext ExportResult(
                        success = false,
                        error = "Could not create MediaStore entry."
                    )

                resolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out) }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                }

                val sizeBytes = tempFile.length()

                ExportResult(
                    success = true,
                    outputUri = uri,
                    displayPath = "Pictures/PrismForge/$outFileName",
                    bytesWritten = sizeBytes
                )
            } finally {
                tempFile.delete()
            }
        } catch (e: Exception) {
            ExportResult(
                success = false,
                error = e.message ?: "Export failed."
            )
        }
    }

    suspend fun createShareIntent(
        context: Context,
        bitmap: Bitmap,
        metadata: PhotoMetadata,
        settings: ExportSettings
    ): Intent? = withContext(Dispatchers.IO) {
        runCatching {
            val baseName = metadata.fileName.substringBeforeLast('.')
            val outFileName = "${baseName}_prismforge.${settings.format.extension}"
            val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val tempFile = File(cacheDir, outFileName)

            FileOutputStream(tempFile).use { fos ->
                bitmap.compress(settings.format.toCompressFormat(), settings.quality, fos)
            }

            if (settings.stripExif && (settings.format == ExportFormat.JPEG || settings.format == ExportFormat.WEBP)) {
                ExifUtils.stripExifInPlace(tempFile)
            }

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile
            )

            Intent(Intent.ACTION_SEND).apply {
                type = settings.format.mimeType
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    private fun ExportFormat.toCompressFormat(): Bitmap.CompressFormat = when (this) {
        ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
        ExportFormat.PNG -> Bitmap.CompressFormat.PNG
        ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
    }
}
