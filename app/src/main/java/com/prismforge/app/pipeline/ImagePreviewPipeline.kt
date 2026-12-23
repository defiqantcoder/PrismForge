package com.prismforge.app.pipeline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import com.prismforge.app.data.ExifUtils
import com.prismforge.app.model.EditParams
import com.prismforge.app.model.HistogramData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * On-device preview pipeline providing instant non-destructive feedback via ColorMatrix
 * and lightweight tone/histogram processing.
 *
 * Phase 4 integration hooks:
 *  1. OpenCV for Android (`org.opencv.*`):
 *     - Convert RGBA -> CIELAB (LAB)
 *     - Gentle CLAHE on L-channel for shadow recovery without blowing out skin tones
 *     - White-balance normalization & low-saturation vibrance on A/B channels
 *  2. ONNX Runtime / LiteRT tiled inference (512x512 tiles with 32px overlap):
 *     - Zero-DCE low-light curve enhancement
 *     - NAFNet denoise pass
 *     - Real-ESRGAN 2x / 4x super-resolution
 */
object ImagePreviewPipeline {

    private const val MAX_PREVIEW_EDGE_PX = 1280

    suspend fun decodePreviewBitmap(
        context: Context,
        uri: Uri?,
        sampleDrawableRes: Int?
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (uri != null) {
            decodeWithImageDecoder(context, uri, MAX_PREVIEW_EDGE_PX)?.let { return@withContext it }
        }
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (uri != null) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
            } else if (sampleDrawableRes != null) {
                BitmapFactory.decodeResource(context.resources, sampleDrawableRes, bounds)
            } else {
                return@withContext null
            }

            val sampleSize = calculateInSampleSize(
                bounds.outWidth,
                bounds.outHeight,
                MAX_PREVIEW_EDGE_PX,
                MAX_PREVIEW_EDGE_PX
            )

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val raw: Bitmap = (if (uri != null) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } else if (sampleDrawableRes != null) {
                BitmapFactory.decodeResource(context.resources, sampleDrawableRes, decodeOpts)
            } else {
                null
            }) ?: return@withContext null

            val scaled = scaleDownIfNeeded(raw, MAX_PREVIEW_EDGE_PX)
            if (uri != null) ExifUtils.applyOrientation(context, uri, scaled) else scaled
        }.getOrNull()
    }

    suspend fun decodeFullResBitmap(
        context: Context,
        uri: Uri?,
        sampleDrawableRes: Int?,
        maxEdgePx: Int = 4096
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (uri != null) {
            decodeWithImageDecoder(context, uri, maxEdgePx)?.let { return@withContext it }
        }
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (uri != null) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
            } else if (sampleDrawableRes != null) {
                BitmapFactory.decodeResource(context.resources, sampleDrawableRes, bounds)
            } else {
                return@withContext null
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx, maxEdgePx)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded: Bitmap = (if (uri != null) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } else if (sampleDrawableRes != null) {
                BitmapFactory.decodeResource(context.resources, sampleDrawableRes, opts)
            } else {
                null
            }) ?: return@withContext null
            if (uri != null) ExifUtils.applyOrientation(context, uri, decoded) else decoded
        }.getOrNull()
    }

    /**
     * Primary decoder on API 28+ (`minSdk = 28`). Handles DNG/RAW, HEIF, AVIF, and WebP
     * with automatic EXIF orientation handling and memory-safe target subsampling.
     */
    private fun decodeWithImageDecoder(
        context: Context,
        uri: Uri,
        maxEdgePx: Int
    ): Bitmap? = runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val longest = max(info.size.width, info.size.height)
            if (longest > maxEdgePx) {
                val sample = calculateInSampleSize(info.size.width, info.size.height, maxEdgePx, maxEdgePx)
                decoder.setTargetSampleSize(sample)
            }
        }.let { decoded ->
            if (decoded.config != Bitmap.Config.ARGB_8888) {
                decoded.copy(Bitmap.Config.ARGB_8888, false).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
        }
    }.getOrNull()

    /**
     * Renders an adjusted bitmap using EditParams. Used both for live preview and export.
     */
    fun applyParams(source: Bitmap, params: EditParams): Bitmap {
        if (params.isDefault) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val matrix = buildColorMatrix(params)
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(source, 0f, 0f, paint)

        // Optional vignette overlay (Effects sub-tab)
        if (params.vignette != 0) {
            val strength = (kotlin.math.abs(params.vignette) / 100f) * 0.55f
            val color = if (params.vignette < 0) Color.BLACK else Color.WHITE
            val alpha = (strength * 255).toInt().coerceIn(0, 160)
            val edgeColor = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
            val radius = max(source.width, source.height) * 0.65f
            val gradient = RadialGradient(
                source.width / 2f,
                source.height / 2f,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, edgeColor),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = gradient
            }
            canvas.drawRect(0f, 0f, source.width.toFloat(), source.height.toFloat(), vignettePaint)
        }

        return output
    }

    /**
     * Builds the Android ColorMatrix representing the current non-destructive EditParams.
     */
    fun buildColorMatrix(params: EditParams): ColorMatrix {
        // Exposure (EV stops -> linear gain clamped safely for preview)
        val evGain = 2.0.pow((params.exposure * 0.72).toDouble()).toFloat().coerceIn(0.35f, 2.8f)

        // Combined contrast from contrast + clarity + dehaze
        val contrastFactor = (
            1f +
                (params.contrast / 100f) * 0.45f +
                (params.clarity / 100f) * 0.14f +
                (params.dehaze / 100f) * 0.22f
            ).coerceIn(0.45f, 1.85f)

        val scale = evGain * contrastFactor
        val contrastOffset = (-0.5f * contrastFactor + 0.5f) * 255f

        // Shadows lift darks; highlights pull down brights; dehaze deepens blacks slightly
        val shadowLift = (params.shadows / 100f) * 26f
        val highlightShift = (params.highlights / 100f) * 18f
        val dehazeBlackPoint = -(params.dehaze / 100f) * 12f
        val lumaOffset = contrastOffset + shadowLift + highlightShift + dehazeBlackPoint

        // Warmth (red/blue balance) and Tint (green/magenta)
        val warmthNorm = params.warmth / 100f
        val tintNorm = params.tint / 100f
        val rBalance = (1f + warmthNorm * 0.14f).coerceIn(0.75f, 1.3f)
        val gBalance = (1f - tintNorm * 0.10f + warmthNorm * 0.02f).coerceIn(0.8f, 1.25f)
        val bBalance = (1f - warmthNorm * 0.16f).coerceIn(0.72f, 1.3f)

        val toneMatrix = ColorMatrix(
            floatArrayOf(
                scale * rBalance, 0f, 0f, 0f, lumaOffset + warmthNorm * 8f,
                0f, scale * gBalance, 0f, 0f, lumaOffset,
                0f, 0f, scale * bBalance, 0f, lumaOffset - warmthNorm * 8f,
                0f, 0f, 0f, 1f, 0f
            )
        )

        // Saturation + Vibrance + slight dehaze color pop
        val sat = (
            1f +
                (params.saturation / 100f) * 0.7f +
                (params.vibrance / 100f) * 0.35f +
                (params.dehaze / 100f) * 0.12f
            ).coerceIn(0f, 2.2f)

        val satMatrix = ColorMatrix().apply { setSaturation(sat) }
        toneMatrix.postConcat(satMatrix)
        return toneMatrix
    }

    /**
     * Computes a compact 32-bin RGB + luminance histogram for the canvas overlay.
     */
    suspend fun computeHistogram(bitmap: Bitmap): HistogramData = withContext(Dispatchers.Default) {
        val bins = 32
        val red = FloatArray(bins)
        val green = FloatArray(bins)
        val blue = FloatArray(bins)
        val luma = FloatArray(bins)

        val stepX = max(1, bitmap.width / 96)
        val stepY = max(1, bitmap.height / 96)

        for (y in 0 until bitmap.height step stepY) {
            for (x in 0 until bitmap.width step stepX) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val yVal = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
                red[(r * bins) / 256] += 1f
                green[(g * bins) / 256] += 1f
                blue[(b * bins) / 256] += 1f
                luma[(yVal * bins) / 256] += 1f
            }
        }

        val maxCount = max(
            max(red.maxOrNull() ?: 1f, green.maxOrNull() ?: 1f),
            max(blue.maxOrNull() ?: 1f, luma.maxOrNull() ?: 1f)
        ).coerceAtLeast(1f)

        HistogramData(
            red = FloatArray(bins) { red[it] / maxCount },
            green = FloatArray(bins) { green[it] / maxCount },
            blue = FloatArray(bins) { blue[it] / maxCount },
            luma = FloatArray(bins) { luma[it] / maxCount }
        )
    }

    private fun calculateInSampleSize(
        outWidth: Int,
        outHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (outHeight > reqHeight || outWidth > reqWidth) {
            val halfHeight = outHeight / 2
            val halfWidth = outWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return max(1, inSampleSize)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val targetW = max(1, (bitmap.width * ratio).toInt())
        val targetH = max(1, (bitmap.height * ratio).toInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }
}
