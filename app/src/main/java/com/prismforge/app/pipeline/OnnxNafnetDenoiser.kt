package com.prismforge.app.pipeline

import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * On-device ONNX Runtime tiled NAFNet denoiser (`filesDir/models/nafnet_denoise.onnx`).
 *
 * When weights are missing or inference fails on a device driver, returns null so callers
 * fall back cleanly to [LowLightDenoiseStage.applyDenoise].
 */
class OnnxNafnetDenoiser(
    private val context: Context,
    private val sessionCache: OnnxSessionCache,
    private val useHardwareAccelerationProvider: () -> Boolean = { true }
) {

    @Volatile
    var lastError: String? = null
        private set

    fun hasInstalledWeights(): Boolean =
        LocalModelRegistry.resolvePrivateModelFile(context, MODEL_FILE) != null

    /**
     * Runs tiled NAFNet inference and blends the denoised result with [source] using [denoisePercent] (0..100).
     * Returns null when weights aren't installed or if inference throws.
     */
    suspend fun denoiseOrNull(source: Bitmap, denoisePercent: Int): Bitmap? = withContext(Dispatchers.Default) {
        val blend = (denoisePercent / 100f).coerceIn(0f, 1f)
        if (blend <= 0.01f) return@withContext null

        val modelFile = LocalModelRegistry.resolvePrivateModelFile(context, MODEL_FILE)
            ?: return@withContext null
        val session = sessionCache.getOrCreate(modelFile, useHardwareAccelerationProvider())
            ?: return@withContext null

        try {
            val denoisedFull = TileProcessor.processTiled(
                source = source,
                scaleFactor = 1,
                tileSize = TileProcessor.DEFAULT_TILE_SIZE,
                overlap = TileProcessor.DEFAULT_OVERLAP
            ) { tile, _ ->
                runSingleTile(session, tile) ?: tile.copy(Bitmap.Config.ARGB_8888, false)
            }

            if (blend >= 0.99f) {
                denoisedFull
            } else {
                val blended = blendBitmaps(source, denoisedFull, blend)
                if (blended !== denoisedFull) denoisedFull.recycle()
                blended
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Synchronous convenience entry point for background enhancer pipelines that already execute
     * on `Dispatchers.Default`.
     */
    fun denoiseBlockingOrNull(source: Bitmap, denoisePercent: Int): Bitmap? {
        lastError = null
        val blend = (denoisePercent / 100f).coerceIn(0f, 1f)
        if (blend <= 0.01f) return null

        val modelFile = LocalModelRegistry.resolvePrivateModelFile(context, MODEL_FILE) ?: return null
        val session = sessionCache.getOrCreate(modelFile, useHardwareAccelerationProvider())
            ?: run {
                lastError = sessionCache.lastError
                return null
            }

        return try {
            val w = source.width
            val h = source.height
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            val overlap = TileProcessor.DEFAULT_OVERLAP
            val trimHalf = overlap / 2
            val specs = TileProcessor.computeTiles(w, h, TileProcessor.DEFAULT_TILE_SIZE, overlap)

            specs.forEach { spec ->
                val crop = Bitmap.createBitmap(source, spec.left, spec.top, spec.width, spec.height)
                val rawTile = runSingleTile(session, crop) ?: crop.copy(Bitmap.Config.ARGB_8888, false)
                if (crop !== source) crop.recycle()

                val denoisedTile = if (rawTile.width != spec.width || rawTile.height != spec.height) {
                    val scaled = Bitmap.createScaledBitmap(rawTile, spec.width, spec.height, true)
                    if (scaled !== rawTile) rawTile.recycle()
                    scaled
                } else {
                    rawTile
                }

                val cropLeft = if (spec.left > 0) trimHalf else 0
                val cropTop = if (spec.top > 0) trimHalf else 0
                val cropRightTrim = if (spec.right < w) trimHalf else 0
                val cropBottomTrim = if (spec.bottom < h) trimHalf else 0
                val drawW = (denoisedTile.width - cropLeft - cropRightTrim).coerceAtLeast(1)
                val drawH = (denoisedTile.height - cropTop - cropBottomTrim).coerceAtLeast(1)

                val trimmed = if (cropLeft != 0 || cropTop != 0 || cropRightTrim != 0 || cropBottomTrim != 0) {
                    Bitmap.createBitmap(denoisedTile, cropLeft, cropTop, drawW, drawH)
                } else {
                    denoisedTile
                }
                canvas.drawBitmap(trimmed, (spec.left + cropLeft).toFloat(), (spec.top + cropTop).toFloat(), paint)
                if (trimmed !== denoisedTile) trimmed.recycle()
                denoisedTile.recycle()
            }

            if (blend >= 0.99f) {
                out
            } else {
                val blended = blendBitmaps(source, out, blend)
                if (blended !== out) out.recycle()
                blended
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            lastError = "NAFNet inference failed: ${t.javaClass.simpleName}: ${t.message}"
            null
        }
    }

    private fun runSingleTile(session: OrtSession, tile: Bitmap): Bitmap? =
        OnnxTileInference.runTile(session, tile)

    private fun blendBitmaps(base: Bitmap, overlay: Bitmap, alpha: Float): Bitmap {
        val w = base.width
        val h = base.height
        val count = w * h
        val a = IntArray(count)
        val b = IntArray(count)
        base.getPixels(a, 0, w, 0, 0, w, h)
        overlay.getPixels(b, 0, w, 0, 0, w, h)

        val inv = 1f - alpha
        val out = IntArray(count)
        for (i in 0 until count) {
            val pa = a[i]
            val pb = b[i]
            val r = (((pa ushr 16) and 0xFF) * inv + ((pb ushr 16) and 0xFF) * alpha).roundToInt().coerceIn(0, 255)
            val g = (((pa ushr 8) and 0xFF) * inv + ((pb ushr 8) and 0xFF) * alpha).roundToInt().coerceIn(0, 255)
            val bl = ((pa and 0xFF) * inv + (pb and 0xFF) * alpha).roundToInt().coerceIn(0, 255)
            out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    companion object {
        const val MODEL_FILE = "nafnet_denoise.onnx"
    }
}
